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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.Test;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public class KafkaA2aBindingConfigTest
{
    private static final long SESSION = 7L;

    @Test
    public void shouldAuthorizeCredentialsExtractedFromExpression()
    {
        final KafkaA2aBindingConfig binding = guarded("Bearer {credentials}");

        assertThat(binding.authorize(1L, 2L, "Bearer token-1"), equalTo(SESSION));
    }

    @Test
    public void shouldAuthorizeCredentialsExtractedFromIdentityExpression()
    {
        final KafkaA2aBindingConfig binding = guarded("{credentials}");

        assertThat(binding.authorize(1L, 2L, "token-1"), equalTo(SESSION));
    }

    @Test
    public void shouldNotAuthorizeCredentialsNotMatchingExpression()
    {
        final KafkaA2aBindingConfig binding = guarded("Bearer {credentials}");

        assertThat(binding.authorize(1L, 2L, "token-1"), equalTo(GuardHandler.NOT_AUTHORIZED));
    }

    @Test
    public void shouldNotAuthorizeMissingCredentials()
    {
        final KafkaA2aBindingConfig binding = guarded("Bearer {credentials}");

        assertThat(binding.authorize(1L, 2L, null), equalTo(GuardHandler.NOT_AUTHORIZED));
    }

    private static KafkaA2aBindingConfig guarded(
        String credentials)
    {
        final GuardHandler guard = mock(GuardHandler.class);
        when(guard.reauthorize(anyLong(), anyLong(), anyLong(), eq("token-1"))).thenReturn(SESSION);
        final EngineContext context = mock(EngineContext.class);
        when(context.supplyGuard(anyLong())).thenReturn(guard);

        final BindingConfig config = io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aBindingConfig.builder()
            .namespace("test")
            .name("kafka_a2a0")
            .kind(KindConfig.REMOTE_SERVER)
            .options()
                .authorization()
                    .name("test0")
                    .credentials(credentials)
                    .build()
                .correlation()
                    .requestsTopic("a2a-requests")
                    .build()
                .build()
            .route()
                .exit("a2a0")
                .build()
            .build();

        config.resolveId = name -> 0L;

        return new KafkaA2aBindingConfig(config, context);
    }
}
