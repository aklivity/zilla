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
package io.aklivity.zilla.runtime.engine.guard;

import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.instanceOf;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import jakarta.json.Json;

import org.agrona.collections.MutableLong;
import org.junit.Test;

import io.aklivity.zilla.config.engine.GenericGuardConfig;
import io.aklivity.zilla.config.engine.GuardConfig;
import io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfig;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.CompletionCallback;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuard;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuardConfig;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuardHandler;

public final class GuardFactoryTest
{
    @Test
    public void shouldLoadAndCreate()
    {
        Configuration config = new Configuration();
        GuardFactory factory = GuardFactory.instantiate();
        Guard guard = factory.create("test", config);

        assertThat(guard, instanceOf(TestGuard.class));
    }

    @Test
    public void shouldReturnNullPreauthorizeByDefault()
    {
        GuardConfig config = GenericGuardConfig.builder().namespace("test").name("test").type("test").build();
        GuardHandler handler = new TestGuardHandler(new TestGuardConfig(config), Runnable::run);

        assertThat(handler.preauthorize(0L, 0L, 0L, 0L, null), nullValue());
    }

    @Test
    public void shouldExpireSessionsByLifetimesInCreationOrder()
    {
        GuardConfig config = GenericGuardConfig.builder().namespace("test").name("test")
            .type("test")
            .options(TestGuardOptionsConfig::builder)
                .credentials("token")
                .lifetimes(List.of(Duration.ofSeconds(10), Duration.ofHours(2)))
                .build()
            .build();
        GuardHandler handler = new TestGuardHandler(new TestGuardConfig(config), Runnable::run);

        long first = handler.reauthorize(0L, 0L, 0L, "token");
        long second = handler.reauthorize(0L, 0L, 0L, "token");
        long third = handler.reauthorize(0L, 0L, 0L, "token");

        assertThat(handler.expiresAt(first) < handler.expiresAt(second), equalTo(true));
        assertThat(handler.expiresAt(third) - handler.expiresAt(second) < 1000L, equalTo(true));
    }

    @Test
    public void shouldDeferAsyncReauthorize()
    {
        GuardConfig config = GenericGuardConfig.builder().namespace("test").name("test").type("test").build();
        Deque<Runnable> dispatched = new ArrayDeque<>();
        GuardHandler handler = new TestGuardHandler(new TestGuardConfig(config), dispatched::offer);

        MutableLong result = new MutableLong(Long.MIN_VALUE);
        MutableLong completedContextId = new MutableLong(Long.MIN_VALUE);
        LongCompletionCallback completion = new LongCompletionCallback()
        {
            @Override
            public void completed(
                long contextId,
                long sessionId)
            {
                completedContextId.value = contextId;
                result.value = sessionId;
            }

            @Override
            public void failed(
                long contextId,
                Throwable ex)
            {
                throw new AssertionError("unexpected failure", ex);
            }
        };

        handler.reauthorize(0L, 0L, 42L, null, completion);

        // the async variant is async unconditionally: the decision is available locally here,
        // yet the caller must still not observe it before this call returns
        assertThat("completed on the caller's stack", result.value, equalTo(Long.MIN_VALUE));
        assertThat(dispatched.size(), equalTo(1));

        dispatched.remove().run();

        assertThat(result.value, equalTo(handler.reauthorize(0L, 0L, 42L, null)));
        assertThat(completedContextId.value, equalTo(42L));
    }

    @Test
    public void shouldDeferAsyncPreauthorize()
    {
        Deque<Runnable> dispatched = new ArrayDeque<>();
        TestGuardConfig config = preauthorizeConfig("https://issuer.example.com/authorize?redirect_uri=replace.me");
        GuardHandler handler = new TestGuardHandler(config, dispatched::offer);

        MutableLong completedContextId = new MutableLong(Long.MIN_VALUE);
        String[] completed = new String[1];
        CompletionCallback<String> completion = new CompletionCallback<>()
        {
            @Override
            public void completed(
                long contextId,
                String url)
            {
                completedContextId.value = contextId;
                completed[0] = url;
            }

            @Override
            public void failed(
                long contextId,
                Throwable ex)
            {
                throw new AssertionError("unexpected failure", ex);
            }
        };

        handler.preauthorize(0L, 0L, 42L, 0L, "https://app.example.com/callback", completion);

        assertThat("completed on the caller's stack", completed[0], nullValue());
        assertThat(dispatched.size(), equalTo(1));

        dispatched.remove().run();

        assertThat(completed[0], equalTo(handler.preauthorize(0L, 0L, 42L, 0L, "https://app.example.com/callback")));
        assertThat(completed[0], equalTo(
            "https://issuer.example.com/authorize?redirect_uri=https%3A%2F%2Fapp.example.com%2Fcallback"));
        assertThat(completedContextId.value, equalTo(42L));
    }

    @Test
    public void shouldDeferAsyncPreauthorizeNotApplicable()
    {
        Deque<Runnable> dispatched = new ArrayDeque<>();
        GuardConfig config = GenericGuardConfig.builder().namespace("test").name("test").type("test").build();
        GuardHandler handler = new TestGuardHandler(new TestGuardConfig(config), dispatched::offer);

        MutableLong completedContextId = new MutableLong(Long.MIN_VALUE);
        String[] completed = new String[] { "pending" };
        handler.preauthorize(0L, 0L, 7L, 0L, null, new CompletionCallback<>()
        {
            @Override
            public void completed(
                long contextId,
                String url)
            {
                completedContextId.value = contextId;
                completed[0] = url;
            }

            @Override
            public void failed(
                long contextId,
                Throwable ex)
            {
                throw new AssertionError("unexpected failure", ex);
            }
        });

        assertThat(completed[0], equalTo("pending"));

        dispatched.remove().run();

        assertThat(completed[0], nullValue());
        assertThat(completedContextId.value, equalTo(7L));
    }

    @Test
    public void shouldBridgeBoxedCompletionToPrimitive()
    {
        MutableLong primitive = new MutableLong(Long.MIN_VALUE);
        LongCompletionCallback completion = new LongCompletionCallback()
        {
            @Override
            public void completed(
                long contextId,
                long sessionId)
            {
                primitive.value = sessionId;
            }

            @Override
            public void failed(
                long contextId,
                Throwable ex)
            {
                throw new AssertionError(ex);
            }
        };

        // exercise the default Long-bridge on LongCompletionCallback
        completion.completed(7L, Long.valueOf(123L));

        assertThat(primitive.value, equalTo(123L));
    }

    @Test
    public void shouldResolveIdentityAndAttributesForAuthorizedSession()
    {
        GuardHandler handler = guardWithIdentityAndAttribute(true);

        assertThat(handler.identity(1L), equalTo("alice"));
        assertThat(handler.attribute(1L, "tenant"), equalTo(Json.createValue("acme")));
    }

    @Test
    public void shouldNotResolveIdentityOrAttributesWithoutAuthorizationWhenCredentialsConfigured()
    {
        GuardHandler handler = guardWithIdentityAndAttribute(true);

        assertThat(handler.identity(0L), nullValue());
        assertThat(handler.attribute(0L, "tenant"), nullValue());
    }

    @Test
    public void shouldResolveIdentityAndAttributesWithoutAuthorizationWhenCredentialsNotConfigured()
    {
        GuardHandler handler = guardWithIdentityAndAttribute(false);

        assertThat(handler.identity(0L), equalTo("alice"));
        assertThat(handler.attribute(0L, "tenant"), equalTo(Json.createValue("acme")));
    }

    @Test
    public void shouldNotResolveCredentialsWithoutAuthorizationWhenNotInjected()
    {
        GuardHandler handler = guardWithIdentityAndAttribute(true);

        assertThat(handler.credentials(0L), nullValue());
        assertThat(handler.credentials(1L), equalTo("token"));
    }

    @Test
    public void shouldResolveInjectedIdentityAndCredentialsWithoutAuthorization()
    {
        GuardHandler handler = guardWithInject(true);

        assertThat(handler.identity(0L), equalTo("service"));
        assertThat(handler.credentials(0L), equalTo("service-secret"));
    }

    @Test
    public void shouldResolveConfiguredIdentityAndCredentialsForAuthorizedSessionWhenInjectConfigured()
    {
        GuardHandler handler = guardWithInject(true);

        assertThat(handler.identity(1L), equalTo("alice"));
        assertThat(handler.credentials(1L), equalTo("token"));
    }

    @Test
    public void shouldResolveInjectedIdentityWithoutAuthorizationWhenCredentialsNotConfigured()
    {
        GuardHandler handler = guardWithInject(false);

        assertThat(handler.identity(0L), equalTo("service"));
        assertThat(handler.credentials(0L), equalTo("service-secret"));
        assertThat(handler.identity(1L), equalTo("alice"));
    }

    private static GuardHandler guardWithIdentityAndAttribute(
        boolean credentials)
    {
        GuardConfig config = GenericGuardConfig.builder()
            .namespace("test")
            .name("test")
            .type("test")
            .options(TestGuardOptionsConfig::builder)
                .credentials(credentials ? "token" : null)
                .identity("alice")
                .attribute("tenant", "acme")
                .build()
            .build();
        return new TestGuardHandler(new TestGuardConfig(config), Runnable::run);
    }

    private static GuardHandler guardWithInject(
        boolean credentials)
    {
        GuardConfig config = GenericGuardConfig.builder()
            .namespace("test")
            .name("test")
            .type("test")
            .options(TestGuardOptionsConfig::builder)
                .credentials(credentials ? "token" : null)
                .identity("alice")
                .inject()
                    .identity("service")
                    .credentials("service-secret")
                    .build()
                .build()
            .build();
        return new TestGuardHandler(new TestGuardConfig(config), Runnable::run);
    }

    private static TestGuardConfig preauthorizeConfig(
        String preauthorize)
    {
        GuardConfig config = GenericGuardConfig.builder()
            .namespace("test")
            .name("test")
            .type("test")
            .options(TestGuardOptionsConfig::builder)
                .preauthorize(preauthorize)
                .build()
            .build();
        return new TestGuardConfig(config);
    }
}
