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

import java.util.regex.Pattern;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import io.aklivity.zilla.config.binding.a2a.A2aAuthorizationConfig;
import io.aklivity.zilla.config.binding.a2a.A2aClientPushConfig;
import io.aklivity.zilla.config.binding.a2a.A2aClientPushConfigBuilder;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class A2aClientPushConfigAdapter extends ConfigAdapter<A2aClientPushConfig, JsonObject>
{
    private static final String URL_NAME = "url";
    private static final String STORE_NAME = "store";
    private static final String AUTHORIZATION_NAME = "authorization";
    private static final Pattern CREDENTIALS_FORM = Pattern.compile("^\\S+ \\S.*$");

    private final A2aAuthorizationConfigAdapter authorization = new A2aAuthorizationConfigAdapter();

    @Override
    public JsonObject adaptToJson(
        A2aClientPushConfig push)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(URL_NAME, push.url);
        object.add(STORE_NAME, push.store);

        if (push.authorization != null)
        {
            object.add(AUTHORIZATION_NAME, authorization.adaptToJson(push.authorization));
        }

        return object.build();
    }

    @Override
    public A2aClientPushConfig adaptFromJson(
        JsonObject object)
    {
        A2aClientPushConfigBuilder<A2aClientPushConfig> builder = A2aClientPushConfig.builder()
            .url(object.getString(URL_NAME))
            .store(object.getString(STORE_NAME));

        if (object.containsKey(AUTHORIZATION_NAME))
        {
            final A2aAuthorizationConfig adapted = authorization.adaptFromJson(object.getJsonObject(AUTHORIZATION_NAME));

            if (!CREDENTIALS_FORM.matcher(adapted.credentials).matches())
            {
                throw new IllegalArgumentException("push authorization credentials must be '<scheme> <value>': " +
                    adapted.credentials);
            }

            builder.authorization(adapted);
        }

        return builder.build();
    }
}
