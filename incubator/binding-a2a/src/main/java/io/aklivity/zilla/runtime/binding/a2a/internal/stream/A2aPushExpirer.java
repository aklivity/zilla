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
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import java.io.Closeable;
import java.time.Duration;

import io.aklivity.zilla.runtime.engine.store.StoreHandler;

final class A2aPushExpirer
{
    private final StoreHandler store;
    private final String idPrefix;
    private final String gonePrefix;
    private final Duration goneTtl;

    A2aPushExpirer(
        StoreHandler store,
        String idPrefix,
        String gonePrefix,
        Duration goneTtl)
    {
        this.store = store;
        this.idPrefix = idPrefix;
        this.gonePrefix = gonePrefix;
        this.goneTtl = goneTtl;
    }

    Closeable attach()
    {
        return store.expire(idPrefix, this::onExpired);
    }

    private void onExpired(
        String key,
        String value)
    {
        store.put(gonePrefix + key.substring(idPrefix.length()), "expired", goneTtl, ignored -> {});
    }
}
