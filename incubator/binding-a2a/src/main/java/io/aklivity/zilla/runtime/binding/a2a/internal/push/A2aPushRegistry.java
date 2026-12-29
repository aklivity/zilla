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

package io.aklivity.zilla.runtime.binding.a2a.internal.push;

import static io.aklivity.zilla.runtime.engine.store.StoreHandler.NO_EXPIRY;

import java.util.function.Consumer;

import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler.Expiration;

public final class A2aPushRegistry
{
    private static final String RECORD_KEY_PREFIX = "a2a/push/id/";
    private static final String SCOPED_KEY_PREFIX = "a2a/push/ref/";

    private final StoreHandler store;

    public A2aPushRegistry(
        StoreHandler store)
    {
        this.store = store;
    }

    public void find(
        String pushId,
        Consumer<A2aPushRecord> found)
    {
        store.get(RECORD_KEY_PREFIX + pushId, (key, value) -> found.accept(value != null ? A2aPushRecord.of(value) : null));
    }

    public void pushIdOf(
        String scopedConfigId,
        Consumer<String> found)
    {
        store.get(SCOPED_KEY_PREFIX + scopedConfigId, (key, value) -> found.accept(value));
    }

    public void register(
        String pushId,
        A2aPushRecord record,
        Runnable registered)
    {
        store.put(RECORD_KEY_PREFIX + pushId, record.toJson(), NO_EXPIRY, Expiration.UNTRACKED,
            recordKey -> store.put(SCOPED_KEY_PREFIX + record.scopedConfigId(), pushId, NO_EXPIRY, Expiration.UNTRACKED,
                scopedKey -> registered.run()));
    }

    public void remove(
        String pushId,
        String scopedConfigId,
        Runnable removed)
    {
        store.delete(RECORD_KEY_PREFIX + pushId,
            recordKey -> store.delete(SCOPED_KEY_PREFIX + scopedConfigId, scopedKey -> removed.run()));
    }
}
