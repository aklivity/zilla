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

import java.util.List;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaConditionConfig;

public final class A2aKafkaConditionMatcher
{
    private final List<String> agent;
    private final List<String> operation;

    public A2aKafkaConditionMatcher(
        A2aKafkaConditionConfig condition)
    {
        this.agent = condition.agent;
        this.operation = condition.operation;
    }

    public boolean matches(
        String agent,
        A2aKafkaOperation operation)
    {
        return (this.agent == null || this.agent.contains(agent)) &&
            (this.operation == null || this.operation.contains(operation.named));
    }
}
