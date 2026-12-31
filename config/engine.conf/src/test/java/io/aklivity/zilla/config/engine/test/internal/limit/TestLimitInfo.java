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
package io.aklivity.zilla.config.engine.test.internal.limit;

import java.net.URL;
import java.util.List;

import jakarta.json.JsonObject;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.LimitInfo;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.test.internal.limit.config.TestLimitOptionsConfigAdapter;

public final class TestLimitInfo implements LimitInfo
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
        return getClass().getResource("test.schema.patch.json");
    }

    @Override
    public ConfigAdapter<OptionsConfig, JsonObject> options()
    {
        return new TestLimitOptionsConfigAdapter();
    }

    @Override
    public List<String> aliases()
    {
        return List.of();
    }
}
