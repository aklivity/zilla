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
package io.aklivity.zilla.config.limit.quota;

import static java.util.Collections.emptyList;

import java.util.Map;

import io.aklivity.zilla.config.engine.OptionsConfig;

public final class QuotaOptionsConfig extends OptionsConfig
{
    public final String counter;
    public final String allowance;
    public final String tier;
    public final Map<String, String> tiers;
    public final QuotaPeriod period;
    public final String anchor;

    public QuotaOptionsConfig(
        String counter,
        String allowance,
        String tier,
        Map<String, String> tiers,
        QuotaPeriod period,
        String anchor)
    {
        super(Map.of(), emptyList());
        this.counter = counter;
        this.allowance = allowance;
        this.tier = tier;
        this.tiers = tiers;
        this.period = period;
        this.anchor = anchor;
    }
}
