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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal;

import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.binding.BindingFactorySpi;

public final class KafkaA2aBindingFactorySpi implements BindingFactorySpi
{
    @Override
    public String type()
    {
        return KafkaA2aBinding.TYPE;
    }

    @Override
    public KafkaA2aBinding create(
        Configuration config)
    {
        return new KafkaA2aBinding(new KafkaA2aConfiguration(config));
    }
}
