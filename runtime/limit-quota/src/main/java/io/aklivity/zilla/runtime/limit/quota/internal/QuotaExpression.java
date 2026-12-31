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
package io.aklivity.zilla.runtime.limit.quota.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.JsonNumber;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

/**
 * Text with embedded references to the identity or attributes of a guarded caller.
 */
final class QuotaExpression
{
    private static final Pattern PATTERN =
        Pattern.compile("\\$\\{guarded(?:\\['(?<guard>[^']+)'\\])?\\.(?:identity|attributes\\.(?<attribute>[^}]+))\\}");

    private final List<Part> parts;

    QuotaExpression(
        String text,
        ToLongFunction<String> resolveId)
    {
        this.parts = new ArrayList<>();

        final Matcher matcher = PATTERN.matcher(text);
        int start = 0;
        while (matcher.find())
        {
            if (matcher.start() > start)
            {
                parts.add(new Part(text.substring(start, matcher.start()), false, 0L, null));
            }

            final String guard = matcher.group("guard");
            final long guardId = guard != null ? resolveId.applyAsLong(guard) : 0L;
            parts.add(new Part(null, true, guardId, matcher.group("attribute")));
            start = matcher.end();
        }

        if (start < text.length() || parts.isEmpty())
        {
            parts.add(new Part(text.substring(start), false, 0L, null));
        }
    }

    static boolean requiresGuard(
        String text)
    {
        boolean required = false;

        if (text != null)
        {
            final Matcher matcher = PATTERN.matcher(text);
            while (!required && matcher.find())
            {
                required = matcher.group("guard") == null;
            }
        }

        return required;
    }

    // null when any reference has no value for this caller
    String resolve(
        LongFunction<GuardHandler> supplyGuard,
        long routeGuardId,
        long authorization)
    {
        String result = "";

        for (int index = 0; result != null && index < parts.size(); index++)
        {
            final Part part = parts.get(index);
            final String value = part.reference
                ? resolve(supplyGuard.apply(part.guardId != 0L ? part.guardId : routeGuardId), part, authorization)
                : part.literal;

            result = value != null ? result.isEmpty() ? value : result + value : null;
        }

        return result;
    }

    private static String resolve(
        GuardHandler guard,
        Part part,
        long authorization)
    {
        String value = null;

        if (guard != null)
        {
            if (part.attribute == null)
            {
                value = guard.identity(authorization);
            }
            else
            {
                final JsonValue attribute = guard.attribute(authorization, part.attribute);
                value = attribute instanceof JsonString string ? string.getString()
                    : attribute instanceof JsonNumber number ? number.toString()
                    : null;
            }
        }

        return value;
    }

    private record Part(
        String literal,
        boolean reference,
        long guardId,
        String attribute)
    {
    }
}
