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
package io.aklivity.zilla.config.engine.test.internal.binding.config;

import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.function.Predicate;

import io.aklivity.zilla.config.engine.BindingConfig;

public final class TestBindingConfig
{
    public final long id;
    public final List<TestRouteConfig> routes;
    public final int defer;

    public TestBindingConfig(
        BindingConfig binding)
    {
        this.id = binding.id;
        this.defer = binding.options instanceof TestBindingOptionsConfig options ? options.defer : 0;
        this.routes = binding.routes.stream().map(TestRouteConfig::new).collect(toList());
    }

    public TestRouteConfig resolve(
        long authorization)
    {
        return resolve(authorization, r -> true);
    }

    public TestRouteConfig resolve(
        long authorization,
        Predicate<TestRouteConfig> admit)
    {
        return routes.stream()
            .filter(r -> r.authorized(authorization) && r.when.isEmpty() && admit.test(r))
            .findFirst()
            .orElse(null);
    }
}
