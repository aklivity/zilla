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
package io.aklivity.zilla.config.binding.a2a.kafka.internal;

import java.net.URL;

import jakarta.json.JsonObject;

import io.aklivity.zilla.config.engine.BindingExtInfo;
import io.aklivity.zilla.config.engine.BindingInfo;
import io.aklivity.zilla.config.engine.ConditionConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.WithConfig;
import io.aklivity.zilla.runtime.common.feature.Incubating;

@Incubating
public final class A2aKafkaBindingInfo implements BindingInfo
{
    public static final String TYPE = "a2a-kafka";

    @Override
    public String type()
    {
        return TYPE;
    }

    @Override
    public URL schema()
    {
        return getClass().getResource("schema/a2a_kafka.schema.patch.json");
    }

    @Override
    public ConfigAdapter<OptionsConfig, JsonObject> options()
    {
        return new A2aKafkaOptionsConfigAdapter(extensions().stream().map(BindingExtInfo::options).toList());
    }

    @Override
    public ConfigAdapter<ConditionConfig, JsonObject> condition()
    {
        return new A2aKafkaConditionConfigAdapter();
    }

    @Override
    public ConfigAdapter<WithConfig, JsonObject> with()
    {
        return new A2aKafkaWithConfigAdapter();
    }
}
