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
package io.aklivity.zilla.runtime.guard.jwt.internal;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import io.aklivity.zilla.config.engine.ConfigAdapter;

final class TestUnwrapConfigAdapter extends ConfigAdapter<TestUnwrapConfig, JsonObject>
{
    private static final String ENCODING_NAME = "encoding";

    @Override
    public JsonObject adaptToJson(
        TestUnwrapConfig config)
    {
        return Json.createObjectBuilder().add(ENCODING_NAME, config.encoding).build();
    }

    @Override
    public TestUnwrapConfig adaptFromJson(
        JsonObject object)
    {
        return new TestUnwrapConfig(object.getString(ENCODING_NAME));
    }
}
