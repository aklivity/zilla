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
package io.aklivity.zilla.config.binding.a2a.internal;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.bind.adapter.JsonbAdapter;

import io.aklivity.zilla.config.binding.a2a.A2aTestPushMaskConfig;

public final class A2aTestPushMaskConfigAdapter implements JsonbAdapter<A2aTestPushMaskConfig, JsonObject>
{
    private static final String KEY_NAME = "key";

    @Override
    public JsonObject adaptToJson(
        A2aTestPushMaskConfig mask)
    {
        return Json.createObjectBuilder()
            .add(KEY_NAME, mask.key)
            .build();
    }

    @Override
    public A2aTestPushMaskConfig adaptFromJson(
        JsonObject object)
    {
        return new A2aTestPushMaskConfig(object.getString(KEY_NAME));
    }
}
