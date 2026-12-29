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

package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.Test;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.credentials.KafkaA2aCredentialsProtectionFactory;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public class KafkaA2aBindingConfigTest
{
    private static final long SESSION = 7L;

    @Test
    public void shouldPushWhenNotificationsTopicPresent()
    {
        final KafkaA2aBindingConfig binding = pushed(mock(GuardHandler.class));

        assertThat(binding.pushed(), is(true));
        assertThat(binding.notificationsTopic, equalTo("a2a-notifications"));
    }

    @Test
    public void shouldNotPushWhenNotificationsTopicAbsent()
    {
        final KafkaA2aBindingConfig binding = unpushed();

        assertThat(binding.pushed(), is(false));
        assertThat(binding.notificationsTopic, nullValue());
    }

    @Test
    public void shouldFormatNotificationsCredentialsFromPushAuthorization()
    {
        final GuardHandler guard = mock(GuardHandler.class);
        when(guard.credentials(SESSION)).thenReturn("token-2");
        final KafkaA2aBindingConfig binding = pushed(guard);

        assertThat(binding.notificationsCredentials(SESSION), equalTo("Bearer token-2".getBytes(UTF_8)));
    }

    @Test
    public void shouldNotFormatNotificationsCredentialsWithoutPushAuthorization()
    {
        final KafkaA2aBindingConfig binding = unpushed();

        assertThat(binding.notificationsCredentials(SESSION), nullValue());
    }

    private static KafkaA2aBindingConfig pushed(
        GuardHandler guard)
    {
        final EngineContext context = mock(EngineContext.class);
        when(context.supplyGuard(anyLong())).thenReturn(guard);

        final BindingConfig config = io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aBindingConfig.builder()
            .namespace("test")
            .name("kafka_a2a0")
            .kind(KindConfig.REMOTE_SERVER)
            .entry("kafka0")
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .notifications().name("a2a-notifications").build()
                    .build()
                .push()
                    .authorization()
                        .name("test1")
                        .credentials("Bearer {credentials}")
                        .build()
                    .build()
                .build()
            .route()
                .exit("a2a0")
                .build()
            .build();

        config.resolveId = name -> 0L;

        return new KafkaA2aBindingConfig(config, context, new KafkaA2aCredentialsProtectionFactory());
    }

    private static KafkaA2aBindingConfig unpushed()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aBindingConfig.builder()
            .namespace("test")
            .name("kafka_a2a0")
            .kind(KindConfig.REMOTE_SERVER)
            .entry("kafka0")
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .build()
                .build()
            .route()
                .exit("a2a0")
                .build()
            .build();

        config.resolveId = name -> 0L;

        return new KafkaA2aBindingConfig(config, mock(EngineContext.class), new KafkaA2aCredentialsProtectionFactory());
    }
}
