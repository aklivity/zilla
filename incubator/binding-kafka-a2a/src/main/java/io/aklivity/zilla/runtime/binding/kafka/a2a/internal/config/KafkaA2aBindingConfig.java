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

import static io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig.DEFAULT;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.Optional;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;

public final class KafkaA2aBindingConfig
{
    public final long id;
    public final String name;
    public final KindConfig kind;
    public final long entryId;
    public final KafkaA2aOptionsConfig options;
    public final List<KafkaA2aRouteConfig> routes;

    public KafkaA2aBindingConfig(
        BindingConfig binding)
    {
        this.id = binding.id;
        this.name = binding.name;
        this.kind = binding.kind;
        this.entryId = binding.entryId;
        this.options = Optional.ofNullable(binding.options)
            .map(KafkaA2aOptionsConfig.class::cast)
            .orElse(DEFAULT);
        this.routes = binding.routes.stream().map(KafkaA2aRouteConfig::new).collect(toList());
    }
}
