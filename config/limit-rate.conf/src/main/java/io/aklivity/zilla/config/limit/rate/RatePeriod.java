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
package io.aklivity.zilla.config.limit.rate;

public enum RatePeriod
{
    SECOND(1_000L),
    MINUTE(60_000L),
    HOUR(3_600_000L);

    private final long millis;

    RatePeriod(
        long millis)
    {
        this.millis = millis;
    }

    public long millis()
    {
        return millis;
    }
}
