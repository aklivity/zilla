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
package io.aklivity.zilla.config.engine.test.internal.guard;

import java.net.URL;
import java.util.Map;

import io.aklivity.zilla.config.engine.ConfigExtAdapter;
import io.aklivity.zilla.config.engine.GuardExtInfo;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class TestGuardExtInfo implements GuardExtInfo
{
    public static final String TYPE = "test";

    @Override
    public String type()
    {
        return TYPE;
    }

    @Override
    public URL schema()
    {
        return getClass().getResource("testext.schema.patch.json");
    }

    @Override
    public ConfigExtAdapter<OptionsConfig> adapter()
    {
        return new ConfigExtAdapter<>(Map.of());
    }
}
