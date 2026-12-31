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
package io.aklivity.zilla.config.limit.quota.internal;

import java.net.URL;
import java.util.List;

import jakarta.json.JsonObject;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.LimitInfo;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class QuotaLimitInfo implements LimitInfo
{
    @Override
    public String type()
    {
        return "quota";
    }

    @Override
    public URL schema()
    {
        return getClass().getResource("schema/quota.schema.patch.json");
    }

    @Override
    public ConfigAdapter<OptionsConfig, JsonObject> options()
    {
        return new QuotaOptionsConfigAdapter();
    }

    @Override
    public List<String> aliases()
    {
        return List.of();
    }
}
