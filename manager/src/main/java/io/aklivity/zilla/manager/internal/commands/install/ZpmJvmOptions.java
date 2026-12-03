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
package io.aklivity.zilla.manager.internal.commands.install;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import io.aklivity.zilla.manager.internal.commands.install.cache.ZpmModule;

final class ZpmJvmOptions
{
    static final String DESCRIPTOR = "META-INF/zpm/jvm-options";

    private static final String MODULE_TOKEN = "${module}";
    private static final String ADD_OPENS = "--add-opens=";
    private static final String ADD_EXPORTS = "--add-exports=";
    private static final String ENABLE_NATIVE_ACCESS = "--enable-native-access=";
    private static final List<String> SUPPORTED = List.of(ADD_OPENS, ADD_EXPORTS, ENABLE_NATIVE_ACCESS);

    static Map<ZpmModule, List<String>> read(
        Collection<ZpmModule> modules) throws IOException
    {
        final Map<ZpmModule, List<String>> declared = new IdentityHashMap<>();

        for (ZpmModule module : modules)
        {
            if (module.paths.size() == 1)
            {
                final List<String> lines = read(module.paths.iterator().next());

                if (!lines.isEmpty())
                {
                    declared.put(module, lines);
                }
            }
        }

        return declared;
    }

    static List<String> collect(
        Map<ZpmModule, List<String>> declared,
        Collection<ZpmModule> modules,
        Consumer<String> warning)
    {
        final Map<String, List<String>> declarations = new TreeMap<>();

        for (ZpmModule module : modules)
        {
            final List<String> lines = declared.get(module);

            if (lines != null && module.delegating)
            {
                warning.accept(String.format("ignoring jvm options of %s, merged into the delegate module", module.id));
            }
            else if (lines != null)
            {
                declarations.put(module.name, lines);
            }
        }

        return merge(declarations);
    }

    static List<String> merge(
        Map<String, List<String>> declarations)
    {
        final Set<String> options = new LinkedHashSet<>();
        final Set<String> nativeAccess = new LinkedHashSet<>();

        for (Map.Entry<String, List<String>> declaration : new TreeMap<>(declarations).entrySet())
        {
            final String module = declaration.getKey();

            for (String declared : declaration.getValue())
            {
                final String line = declared.trim();

                if (!line.isEmpty() && !line.startsWith("#"))
                {
                    final String option = line.replace(MODULE_TOKEN, module);
                    final String kind = SUPPORTED.stream()
                        .filter(option::startsWith)
                        .filter(k -> option.length() > k.length())
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(String.format(
                            "%s: unsupported jvm option \"%s\", expected one of %s followed by a value",
                            module, line, SUPPORTED)));

                    if (ENABLE_NATIVE_ACCESS.equals(kind))
                    {
                        nativeAccess.addAll(Arrays.asList(option.substring(kind.length()).split(",")));
                    }
                    else
                    {
                        options.add(option);
                    }
                }
            }
        }

        final List<String> merged = new ArrayList<>(options);

        if (!nativeAccess.isEmpty())
        {
            merged.add(ENABLE_NATIVE_ACCESS + String.join(",", nativeAccess));
        }

        return merged;
    }

    private static List<String> read(
        Path jar) throws IOException
    {
        final List<String> lines = new ArrayList<>();

        try (JarFile file = new JarFile(jar.toFile()))
        {
            final JarEntry entry = file.getJarEntry(DESCRIPTOR);

            if (entry != null)
            {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(entry), UTF_8)))
                {
                    reader.lines().forEach(lines::add);
                }
            }
        }

        return lines;
    }

    private ZpmJvmOptions()
    {
    }
}
