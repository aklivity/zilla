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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.Test;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.credentials.A2aKafkaCredentialsProtectionFactory;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;

public class A2aKafkaBindingConfigTest
{
    private static final long AUTHORIZED = 1L;
    private static final long UNAUTHORIZED = 2L;

    @Test
    public void shouldResolveRouteWhenAuthorized()
    {
        final A2aKafkaBindingConfig binding = guarded();

        final A2aKafkaRouteConfig route = binding.resolve(AUTHORIZED, "finance", A2aKafkaOperation.SEND_MESSAGE);

        assertThat(route.id, equalTo(12L));
    }

    @Test
    public void shouldNotResolveRouteWhenNotAuthorized()
    {
        final A2aKafkaBindingConfig binding = guarded();

        final A2aKafkaRouteConfig route = binding.resolve(UNAUTHORIZED, "finance", A2aKafkaOperation.SEND_MESSAGE);

        assertThat(route, nullValue());
    }

    @Test
    public void shouldResolveRouteWhenNoGuard()
    {
        final A2aKafkaBindingConfig binding = guarded();

        final A2aKafkaRouteConfig route = binding.resolve(UNAUTHORIZED, "weather", A2aKafkaOperation.SEND_MESSAGE);

        assertThat(route.id, equalTo(11L));
    }

    @Test
    public void shouldFormatCredentialsFromExpression()
    {
        final A2aKafkaBindingConfig binding = authorized("Bearer {credentials}");

        assertThat(binding.credentials(AUTHORIZED), equalTo("Bearer token-1".getBytes(UTF_8)));
    }

    @Test
    public void shouldFormatCredentialsFromIdentityExpression()
    {
        final A2aKafkaBindingConfig binding = authorized("{credentials}");

        assertThat(binding.credentials(AUTHORIZED), equalTo("token-1".getBytes(UTF_8)));
    }

    @Test
    public void shouldNotFormatCredentialsWhenNotAuthorized()
    {
        final A2aKafkaBindingConfig binding = authorized("Bearer {credentials}");

        assertThat(binding.credentials(0L), nullValue());
    }

    @Test
    public void shouldNotFormatCredentialsWithoutGuard()
    {
        final A2aKafkaBindingConfig binding = guarded();

        assertThat(binding.credentials(AUTHORIZED), nullValue());
    }

    @Test
    public void shouldAuthorizeNotificationCredentialsWithPushAuthorization()
    {
        final GuardHandler guard = mock(GuardHandler.class);
        final A2aKafkaBindingConfig binding = pushed("Bearer {credentials}", guard);
        final LongCompletionCallback completion = mock(LongCompletionCallback.class);

        assertThat(binding.authorize(3L, 4L, "Bearer token-2".getBytes(UTF_8), completion), is(true));

        verify(guard).reauthorize(eq(3L), anyLong(), eq(4L), eq("token-2"), eq(completion));
    }

    @Test
    public void shouldNotAuthorizeNotificationCredentialsNotMatchingPushAuthorization()
    {
        final GuardHandler guard = mock(GuardHandler.class);
        final A2aKafkaBindingConfig binding = pushed("Bearer {credentials}", guard);

        assertThat(binding.authorize(3L, 4L, "Basic token-2".getBytes(UTF_8), mock(LongCompletionCallback.class)), is(false));
        assertThat(binding.authorize(3L, 4L, null, mock(LongCompletionCallback.class)), is(false));

        verify(guard, never()).reauthorize(anyLong(), anyLong(), anyLong(), any(), any());
    }

    @Test
    public void shouldNotAuthorizeNotificationCredentialsWithoutPushAuthorization()
    {
        final A2aKafkaBindingConfig binding = guarded();

        assertThat(binding.authorize(3L, 4L, "Bearer token-2".getBytes(UTF_8), mock(LongCompletionCallback.class)), is(false));
    }

    @Test
    public void shouldEnablePushWhenNotificationsTopicPresent()
    {
        final A2aKafkaBindingConfig binding = pushed("Bearer {credentials}", mock(GuardHandler.class));

        assertThat(binding.pushed(), is(true));
    }

    @Test
    public void shouldNotEnablePushWhenNotificationsTopicAbsent()
    {
        final A2aKafkaBindingConfig binding = guarded();

        assertThat(binding.pushed(), is(false));
    }

    @Test
    public void shouldResolveCorrelationTopicsWhenWithOmitted()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("x-requests").build()
                    .replies().name("x-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .build()
            .build();

        final A2aKafkaRouteConfig route = route(config);

        assertThat(route.with.topic, equalTo("x-requests"));
        assertThat(route.with.replyTo, equalTo("x-replies"));
        assertThat(route.with.acks, equalTo("in_sync_replicas"));
    }

    @Test
    public void shouldResolveCorrelationTopicsWhenWithOmitsTopics()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("x-requests").build()
                    .replies().name("x-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .with()
                    .acks("leader_only")
                    .build()
                .build()
            .build();

        final A2aKafkaRouteConfig route = route(config);

        assertThat(route.with.topic, equalTo("x-requests"));
        assertThat(route.with.replyTo, equalTo("x-replies"));
        assertThat(route.with.acks, equalTo("leader_only"));
    }

    @Test
    public void shouldResolveWithTopicOverridingOnlyRequestsTopic()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("x-requests").build()
                    .replies().name("x-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .with()
                    .topic("weather-requests")
                    .build()
                .build()
            .build();

        final A2aKafkaRouteConfig route = route(config);

        assertThat(route.with.topic, equalTo("weather-requests"));
        assertThat(route.with.replyTo, equalTo("x-replies"));
    }

    @Test
    public void shouldResolveWithReplyToOverridingOnlyRepliesTopic()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("x-requests").build()
                    .replies().name("x-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .with()
                    .replyTo("weather-replies")
                    .build()
                .build()
            .build();

        final A2aKafkaRouteConfig route = route(config);

        assertThat(route.with.topic, equalTo("x-requests"));
        assertThat(route.with.replyTo, equalTo("weather-replies"));
    }

    @Test
    public void shouldResolveWithTopicsOverridingCorrelationTopics()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("x-requests").build()
                    .replies().name("x-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .with()
                    .topic("weather-requests")
                    .replyTo("weather-replies")
                    .build()
                .build()
            .build();

        final A2aKafkaRouteConfig route = route(config);

        assertThat(route.with.topic, equalTo("weather-requests"));
        assertThat(route.with.replyTo, equalTo("weather-replies"));
    }

    private static A2aKafkaRouteConfig route(
        BindingConfig config)
    {
        config.resolveId = name -> 0L;

        return new A2aKafkaBindingConfig(config, mock(EngineContext.class), new A2aKafkaCredentialsProtectionFactory())
            .routes.get(0);
    }

    private static A2aKafkaBindingConfig authorized(
        String credentials)
    {
        final GuardHandler guard = mock(GuardHandler.class);
        when(guard.credentials(AUTHORIZED)).thenReturn("token-1");
        final EngineContext context = mock(EngineContext.class);
        when(context.supplyGuard(anyLong())).thenReturn(guard);

        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .authorization()
                    .name("test0")
                    .credentials(credentials)
                    .build()
                .topics()
                    .requests().name("a2a-requests").build()
                    .replies().name("a2a-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .with()
                    .topic("a2a-requests")
                    .replyTo("a2a-replies")
                    .build()
                .build()
            .build();

        config.resolveId = name -> 0L;
        config.routes.get(0).id = 11L;
        config.routes.get(0).authorized = (authorization, identity) -> true;

        return new A2aKafkaBindingConfig(config, context, new A2aKafkaCredentialsProtectionFactory());
    }

    private static A2aKafkaBindingConfig pushed(
        String credentials,
        GuardHandler guard)
    {
        final EngineContext context = mock(EngineContext.class);
        when(context.supplyGuard(anyLong())).thenReturn(guard);

        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .replies().name("a2a-replies").build()
                    .notifications().name("a2a-notifications").build()
                    .build()
                .push()
                    .authorization()
                        .name("test1")
                        .credentials(credentials)
                        .build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .build()
            .build();

        config.resolveId = name -> 0L;

        return new A2aKafkaBindingConfig(config, context, new A2aKafkaCredentialsProtectionFactory());
    }

    private static A2aKafkaBindingConfig guarded()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .replies().name("a2a-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .when()
                    .agent("weather")
                    .build()
                .with()
                    .topic("a2a-requests")
                    .replyTo("a2a-replies")
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .when()
                    .agent("finance")
                    .build()
                .with()
                    .topic("a2a-requests")
                    .replyTo("a2a-replies")
                    .build()
                .build()
            .build();

        config.resolveId = name -> 0L;
        config.routes.get(0).id = 11L;
        config.routes.get(0).authorized = (authorization, identity) -> true;
        config.routes.get(1).id = 12L;
        config.routes.get(1).authorized = (authorization, identity) -> authorization == AUTHORIZED;

        return new A2aKafkaBindingConfig(config, mock(EngineContext.class), new A2aKafkaCredentialsProtectionFactory());
    }
}
