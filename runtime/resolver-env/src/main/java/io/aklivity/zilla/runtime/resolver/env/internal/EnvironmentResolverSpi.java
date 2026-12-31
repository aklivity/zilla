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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.aklivity.zilla.runtime.engine.resolver.ResolverSpi;

public class EnvironmentResolverSpi implements ResolverSpi
{
    private static final Pattern ASSIGNMENT = Pattern.compile("(?:export\\s+)?([^=\\s]+)\\s*=\\s*(.*)");
    private static final Pattern DOUBLE_QUOTED = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\".*");
    private static final Pattern SINGLE_QUOTED = Pattern.compile("'([^']*)'.*");
    private static final Pattern ESCAPE = Pattern.compile("\\\\(.)");
    private static final Pattern INLINE_COMMENT = Pattern.compile("\\s+#.*");

    private final Map<String, String> environment;
    private final Map<String, String> defaults;

    public EnvironmentResolverSpi(
        Map<String, String> environment,
        Path file)
    {
        this.environment = environment;
        this.defaults = file != null ? load(file) : Map.of();
    }

    @Override
    public String resolve(
        String var)
    {
        String value = environment.get(var);

        if (value == null)
        {
            value = defaults.get(var);
        }

        if (value == null)
        {
            System.err.println("Environment variable %s is not set.".formatted(var));
        }
        else if (value.isEmpty() || value.isBlank())
        {
            System.err.println("Environment variable %s is empty.".formatted(var));
        }

        return value;
    }

    private static Map<String, String> load(
        Path file)
    {
        final Map<String, String> variables = new HashMap<>();

        try
        {
            final List<String> lines = Files.readAllLines(file);

            for (String line : lines)
            {
                final Matcher assignment = ASSIGNMENT.matcher(line.strip());

                if (!line.strip().startsWith("#") && assignment.matches())
                {
                    variables.put(assignment.group(1), decode(assignment.group(2)));
                }
            }
        }
        catch (IOException ex)
        {
            System.err.println("Environment file %s is not readable.".formatted(file));
        }

        return variables;
    }

    private static String decode(
        String value)
    {
        final Matcher doubleQuoted = DOUBLE_QUOTED.matcher(value);
        final Matcher singleQuoted = SINGLE_QUOTED.matcher(value);

        return doubleQuoted.matches() ? unescape(doubleQuoted.group(1)) :
            singleQuoted.matches() ? singleQuoted.group(1) :
            INLINE_COMMENT.matcher(value).replaceFirst("").strip();
    }

    private static String unescape(
        String value)
    {
        return ESCAPE.matcher(value).replaceAll(match -> switch (match.group(1))
        {
        case "n" -> "\n";
        case "t" -> "\t";
        case "r" -> "\r";
        default -> Matcher.quoteReplacement(match.group(1));
        });
    }
}
