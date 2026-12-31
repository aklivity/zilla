/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.resolver.env.internal;

import java.nio.file.Path;

import io.aklivity.zilla.runtime.engine.Configuration;

public class EnvironmentConfiguration extends Configuration
{
    private static final ConfigurationDef ENVIRONMENT_CONFIG;

    public static final PropertyDef<Path> ENVIRONMENT_FILE;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.resolver.env");
        ENVIRONMENT_FILE = config.property(Path.class, "file", Path::of, (Path) null);
        ENVIRONMENT_CONFIG = config;
    }

    public EnvironmentConfiguration(
        Configuration config)
    {
        super(ENVIRONMENT_CONFIG, config);
    }

    public Path file()
    {
        return ENVIRONMENT_FILE.get(this);
    }
}
