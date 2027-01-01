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
import static org.hamcrest.Matchers.sameInstance;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.A2aBindingConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public class A2aClientBindingConfigTest
{
    private static final long AUTHORIZED = 1L;

    private final EngineContext context = mock(EngineContext.class);
    private final GuardHandler guard = mock(GuardHandler.class);

    @Test
    public void shouldDefaultOptions()
    {
        final A2aClientBindingConfig binding = new A2aClientBindingConfig(bare(), context);

        assertThat(binding.guard, nullValue());
        assertThat(binding.serverScheme, nullValue());
        assertThat(binding.serverAuthority, nullValue());
        assertThat(binding.serverPath, nullValue());
        assertThat(binding.authorizationOf("token-1"), nullValue());
        assertThat(binding.authorizationOf(null), nullValue());
    }

    @Test
    public void shouldResolveServer()
    {
        assertThat(server("http://localhost:8080/a2a").serverAuthority, equalTo("localhost:8080"));
        assertThat(server("http://localhost:8080/a2a").serverScheme, equalTo("http"));
        assertThat(server("http://localhost:8080/a2a").serverPath, equalTo("/a2a"));
        assertThat(server("https://weather.example.com").serverAuthority, equalTo("weather.example.com:443"));
        assertThat(server("https://weather.example.com").serverPath, equalTo(""));
        assertThat(server("http://weather.example.com/").serverAuthority, equalTo("weather.example.com:80"));
        assertThat(server("http://weather.example.com/a2a/").serverPath, equalTo("/a2a"));
    }

    @Test
    public void shouldAuthorizeWithStaticCredentials()
    {
        final BindingConfig config = A2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.CLIENT)
            .options()
                .server("http://localhost:8080/a2a")
                .authorization()
                    .name("test0")
                    .credentials("Bearer static-token")
                    .build()
                .build()
            .build();
        config.id = 1L;
        config.resolveId = name -> 7L;
        when(context.supplyGuard(7L)).thenReturn(guard);

        final A2aClientBindingConfig binding = new A2aClientBindingConfig(config, context);

        assertThat(binding.guard, sameInstance(guard));
        assertThat(binding.authorizationOf(null), equalTo("Bearer static-token"));
        assertThat(binding.authorizationOf("ignored"), equalTo("Bearer static-token"));
    }

    @Test
    public void shouldResolveFirstAuthorizedOperationRoute()
    {
        final A2aClientBindingConfig binding = guarded();

        assertThat(binding.resolve("SendStreamingMessage", AUTHORIZED).id, equalTo(11L));
        assertThat(binding.resolve("SendStreamingMessage", 0L).id, equalTo(12L));
        assertThat(binding.resolve("SendMessage", AUTHORIZED).id, equalTo(12L));
    }

    @Test
    public void shouldNotResolveWhenNoRouteAuthorized()
    {
        final BindingConfig config = A2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.CLIENT)
            .route()
                .exit("net0")
                .guarded()
                    .name("test0")
                    .role("agents:all")
                    .build()
                .build()
            .build();
        config.routes.get(0).authorized = (authorization, identity) -> authorization == AUTHORIZED;

        final A2aClientBindingConfig binding = new A2aClientBindingConfig(config, context);

        assertThat(binding.resolve("SendMessage", 0L), nullValue());
        assertThat(binding.resolve("SendMessage", AUTHORIZED), org.hamcrest.Matchers.notNullValue());
    }

    @Test
    public void shouldDescribeRolesOfOperations()
    {
        final A2aClientBindingConfig binding = guarded();

        assertThat(binding.rolesOf("SendStreamingMessage"), contains("agents:forecast"));
        assertThat(binding.rolesOf("SendMessage"), empty());
    }

    @Test
    public void shouldFallThroughToUnguardedRoute()
    {
        final A2aClientBindingConfig binding = guarded();

        assertThat(binding.permits("SendStreamingMessage", 0L), equalTo(true));
        assertThat(binding.routes("SendStreamingMessage"), equalTo(true));
    }

    @Test
    public void shouldDenyOperationsWhenNoRouteAuthorized()
    {
        final BindingConfig config = A2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.CLIENT)
            .route()
                .exit("net0")
                .when()
                    .operation(List.of("GetAgentCard"))
                    .build()
                .guarded()
                    .name("test0")
                    .role("agents:all")
                    .build()
                .build()
            .build();
        config.routes.get(0).authorized = (authorization, identity) -> authorization == AUTHORIZED;

        final A2aClientBindingConfig binding = new A2aClientBindingConfig(config, context);

        assertThat(binding.permits("GetAgentCard", 0L), equalTo(false));
        assertThat(binding.permits("GetAgentCard", AUTHORIZED), equalTo(true));
        assertThat(binding.routes("GetAgentCard"), equalTo(true));
        assertThat(binding.routes("SendMessage"), equalTo(false));
    }

    private A2aClientBindingConfig guarded()
    {
        final BindingConfig config = A2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.CLIENT)
            .options()
                .server("http://localhost:8080/a2a")
                .build()
            .route()
                .exit("net0")
                .when()
                    .operation(List.of("SendStreamingMessage"))
                    .build()
                .guarded()
                    .name("test0")
                    .role("agents:forecast")
                    .build()
                .build()
            .route()
                .exit("net0")
                .build()
            .build();
        config.routes.get(0).id = 11L;
        config.routes.get(0).authorized = (authorization, identity) -> authorization == AUTHORIZED;
        config.routes.get(1).id = 12L;
        config.routes.get(1).authorized = (authorization, identity) -> true;

        return new A2aClientBindingConfig(config, context);
    }

    @Test
    public void shouldMatchPushCallbackWithDefaultPorts()
    {
        final A2aClientBindingConfig https = push("https://Gateway.example.com/agents/push/");
        final A2aClientBindingConfig http = push("http://gateway.example.com/agents/push");
        final A2aClientBindingConfig explicit = push("https://gateway.example.com:443/agents/push");

        assertThat(https.pushIdOf("https", "gateway.example.com", "/agents/push/abc"), equalTo("abc"));
        assertThat(https.pushIdOf("https", "GATEWAY.example.com:443", "/agents/push/abc"), equalTo("abc"));
        assertThat(https.pushIdOf("https", "gateway.example.com:8443", "/agents/push/abc"), nullValue());
        assertThat(http.pushIdOf("http", "gateway.example.com:80", "/agents/push/abc"), equalTo("abc"));
        assertThat(http.pushIdOf("http", "gateway.example.com:443", "/agents/push/abc"), nullValue());
        assertThat(explicit.pushIdOf("https", "gateway.example.com", "/agents/push/abc"), equalTo("abc"));
    }

    @Test
    public void shouldNotMatchPushCallbackOnMismatch()
    {
        final A2aClientBindingConfig binding = push("https://gateway.example.com/agents/push");

        assertThat(binding.pushIdOf("http", "gateway.example.com", "/agents/push/abc"), nullValue());
        assertThat(binding.pushIdOf(null, "gateway.example.com", "/agents/push/abc"), nullValue());
        assertThat(binding.pushIdOf("https", null, "/agents/push/abc"), nullValue());
        assertThat(binding.pushIdOf("https", "gateway.other.example.com", "/agents/push/abc"), nullValue());
        assertThat(binding.pushIdOf("https", "gateway.example.com:", "/agents/other/abc"), nullValue());
        assertThat(binding.pushIdOf("https", "gateway.example.com", "/agents/push/abc/def"), nullValue());
        assertThat(binding.pushIdOf("https", "gateway.example.com", "/agents/push"), nullValue());
        assertThat(binding.pushIdOf("https", "not a host", "/agents/push/abc"), nullValue());
    }

    private A2aClientBindingConfig push(
        String url)
    {
        final BindingConfig config = A2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.CLIENT)
            .options()
                .clientPush()
                    .url(url)
                    .store("push0")
                    .build()
                .build()
            .build();
        config.resolveId = name -> 7L;

        return new A2aClientBindingConfig(config, context);
    }

    private A2aClientBindingConfig server(
        String server)
    {
        final BindingConfig config = A2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.CLIENT)
            .options()
                .server(server)
                .build()
            .build();

        return new A2aClientBindingConfig(config, context);
    }

    private static BindingConfig bare()
    {
        return A2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.CLIENT)
            .build();
    }
}
