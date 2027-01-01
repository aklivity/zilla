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
package io.aklivity.zilla.runtime.binding.a2a.internal.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushProtectionFactory;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

public class A2aBindingConfigTest
{
    private final EngineContext context = mock(EngineContext.class);
    private final A2aPushProtectionFactory protection = new A2aPushProtectionFactory();

    @Test
    public void shouldDeriveAgentFromLastPathSegment()
    {
        final A2aBindingConfig binding = new A2aBindingConfig(server(null), context, protection);

        final A2aTarget target = binding.target("/a2a/weather");

        assertThat(target.base(), equalTo("/a2a"));
        assertThat(target.agent(), equalTo("weather"));
        assertThat(target.path(), equalTo("/a2a/weather"));
        assertThat(binding.secured(), equalTo(false));
    }

    @Test
    public void shouldDeriveAgentIgnoringQueryAndTrailingSlash()
    {
        final A2aBindingConfig binding = new A2aBindingConfig(server(null), context, protection);

        assertThat(binding.target("/a2a/weather?tenant=acme").agent(), equalTo("weather"));
        assertThat(binding.target("/a2a/weather/").agent(), equalTo("weather"));
        assertThat(binding.target("/a2a/weather/?tenant=acme").path(), equalTo("/a2a/weather"));
    }

    @Test
    public void shouldDeriveAgentIgnoringWellKnownSuffix()
    {
        final A2aBindingConfig binding = new A2aBindingConfig(server(null), context, protection);

        assertThat(binding.target("/a2a/weather/.well-known/agent-card.json").agent(), equalTo("weather"));
        assertThat(binding.target("/a2a/weather/.well-known/agent-card.json").base(), equalTo("/a2a"));
        assertThat(binding.target("/a2a/weather/.well-known/agent-card.json?x=1").agent(), equalTo("weather"));
        assertThat(binding.target("/a2a/weather/.well-known/other").agent(), equalTo("weather"));
        assertThat(binding.target("/weather/.well-known/agent-card.json").base(), equalTo(""));
    }

    @Test
    public void shouldDeriveNoAgentFromRoot()
    {
        final A2aBindingConfig binding = new A2aBindingConfig(server(null), context, protection);

        assertThat(binding.target("/").agent(), nullValue());
        assertThat(binding.target("/").path(), equalTo(""));
        assertThat(binding.target(null).agent(), nullValue());
        assertThat(binding.target("/.well-known/agent-card.json").agent(), nullValue());
        assertThat(binding.target("/.well-known/agent-card.json").path(), equalTo(""));
    }

    @Test
    public void shouldDeriveConsentCallbackFromRequest()
    {
        final GuardHandler guard = mock(GuardHandler.class);
        when(context.supplyGuard(anyLong())).thenReturn(guard);
        when(context.supplyStore(anyLong())).thenReturn(mock(StoreHandler.class));

        final A2aBindingConfig binding = new A2aBindingConfig(server(A2aOptionsConfig.builder()
            .authorization()
                .name("test0")
                .credentials("Bearer {credentials}")
                .store("memory0")
                .build()
            .build()), context, protection);

        assertThat(binding.consent(), equalTo(true));
        assertThat(binding.callbackUrl("https", "gateway.example.com", binding.target("/agents/weather")),
            equalTo("https://gateway.example.com/agents/auth/callback"));
        assertThat(binding.callbackUrl("http", "localhost:8080", binding.target("/")),
            equalTo("http://localhost:8080/auth/callback"));
        assertThat(binding.isCallbackPath("/agents/auth/callback"), equalTo(true));
        assertThat(binding.isCallbackPath("/agents/weather"), equalTo(false));
    }

    @Test
    public void shouldDeriveConsentCallbackFromConfiguredCallback()
    {
        final GuardHandler guard = mock(GuardHandler.class);
        when(context.supplyGuard(anyLong())).thenReturn(guard);
        when(context.supplyStore(anyLong())).thenReturn(mock(StoreHandler.class));

        final A2aBindingConfig binding = new A2aBindingConfig(server(A2aOptionsConfig.builder()
            .authorization()
                .name("test0")
                .credentials("Bearer {credentials}")
                .store("memory0")
                .callback("oauth/done")
                .build()
            .build()), context, protection);

        assertThat(binding.callbackUrl("https", "gateway.example.com", binding.target("/agents/weather")),
            equalTo("https://gateway.example.com/agents/oauth/done"));
        assertThat(binding.isCallbackPath("/agents/oauth/done"), equalTo(true));
    }

    @Test
    public void shouldResolveGuard()
    {
        final GuardHandler guard = mock(GuardHandler.class);
        when(context.supplyGuard(anyLong())).thenReturn(guard);

        final A2aBindingConfig binding = new A2aBindingConfig(server(A2aOptionsConfig.builder()
            .authorization()
                .name("test0")
                .credentials("Bearer {credentials}")
                .build()
            .build()), context, protection);

        assertThat(binding.guard, equalTo(guard));
        assertThat(binding.secured(), equalTo(true));
    }

    @Test
    public void shouldRecognizeCardPaths()
    {
        assertThat(A2aBindingConfig.isCardPath("/.well-known/agent-card.json"), equalTo(true));
        assertThat(A2aBindingConfig.isCardPath("/a2a/weather/.well-known/agent-card.json"), equalTo(true));
        assertThat(A2aBindingConfig.isCardPath("/a2a/weather"), equalTo(false));
        assertThat(A2aBindingConfig.isCardPath(null), equalTo(false));
        assertThat(A2aBindingConfig.isCardPath("/.well-known/agent.json"), equalTo(false));
    }

    @Test
    public void shouldResolveAuthorizedRoute()
    {
        final BindingConfig config = server(null);
        final A2aBindingConfig binding = new A2aBindingConfig(config, context, protection);

        assertThat(binding.resolve("SendMessage", 0L).id, equalTo(1L));
        assertThat(binding.resolve("SendMessage", 1L), nullValue());
        assertThat(binding.routes("SendMessage"), equalTo(true));
        assertThat(binding.permits("SendMessage", 0L), equalTo(true));
        assertThat(binding.permits("SendMessage", 1L), equalTo(false));
    }

    @Test
    public void shouldResolveRouteByOperation()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.A2aBindingConfig.builder()
            .namespace("test")
            .name("net0")
            .kind(KindConfig.SERVER)
            .route()
                .exit("app0")
                .when()
                    .operation(List.of("SendStreamingMessage", "GetAgentCard"))
                    .build()
                .guarded()
                    .name("test0")
                    .role("agents:forecast")
                    .build()
                .build()
            .route()
                .exit("app1")
                .when()
                    .operation(List.of("SendMessage"))
                    .build()
                .build()
            .build();
        config.id = 3L;
        config.resolveId = name -> 4L;
        config.routes.get(0).id = 1L;
        config.routes.get(0).authorized = (authorization, identity) -> authorization == 1L;
        config.routes.get(1).id = 2L;
        config.routes.get(1).authorized = (authorization, identity) -> true;

        final A2aBindingConfig binding = new A2aBindingConfig(config, context, protection);

        assertThat(binding.resolve("SendStreamingMessage", 1L).id, equalTo(1L));
        assertThat(binding.resolve("SendStreamingMessage", 0L), nullValue());
        assertThat(binding.resolve("GetAgentCard", 0L), nullValue());
        assertThat(binding.resolve("SendMessage", 0L).id, equalTo(2L));
        assertThat(binding.resolve("GetTask", 1L), nullValue());
        assertThat(binding.routes("GetTask"), equalTo(false));
        assertThat(binding.routes("SendStreamingMessage"), equalTo(true));
        assertThat(binding.rolesOf("SendStreamingMessage"), contains("agents:forecast"));
        assertThat(binding.rolesOf("SendMessage"), empty());
    }

    private static BindingConfig server(
        A2aOptionsConfig options)
    {
        final RouteConfig route = RouteConfig.builder()
            .exit("app0")
            .build();
        route.id = 1L;
        route.authorized = (authorization, identity) -> authorization == 0L;

        final BindingConfig binding = io.aklivity.zilla.config.binding.a2a.A2aBindingConfig.builder()
            .namespace("test")
            .name("net0")
            .kind(KindConfig.SERVER)
            .options(options)
            .route(route)
            .build();
        binding.id = 2L;
        binding.resolveId = name -> 3L;
        return binding;
    }
}
