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
package io.aklivity.zilla.runtime.engine.internal.registry;

import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.JsonNumber;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.engine.AttributeConfig;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

/**
 * Records the metrics of one limit as applied by one route.
 * <p>
 * The dimensions of a series are those of the limit, the binding's attributes and the limit's
 * attributes, ordered by name so that one set of values always makes one label. An attribute that
 * does not resolve is left off.
 * </p>
 */
final class LimitTelemetry
{
    private static final Pattern REFERENCE =
        Pattern.compile("\\$\\{guarded(?:\\['(?<guard>[^']+)'\\])?\\.(?:identity|attributes\\.(?<attribute>[^}]+))\\}");

    private final String limit;
    private final String measure;
    private final List<AttributeConfig> bindingAttributes;
    private final List<AttributeConfig> limitAttributes;
    private final ToLongFunction<String> resolveId;
    private final LongFunction<GuardHandler> supplyGuard;
    private final long guardId;
    private final Recorder units;
    private final Recorder operations;
    private final Recorder bytes;
    private final Recorder refused;

    LimitTelemetry(
        String limit,
        String measure,
        List<AttributeConfig> bindingAttributes,
        List<AttributeConfig> limitAttributes,
        ToLongFunction<String> resolveId,
        LongFunction<GuardHandler> supplyGuard,
        long guardId,
        Recorder units,
        Recorder operations,
        Recorder bytes,
        Recorder refused)
    {
        this.limit = limit;
        this.measure = measure;
        this.bindingAttributes = bindingAttributes;
        this.limitAttributes = limitAttributes;
        this.resolveId = resolveId;
        this.supplyGuard = supplyGuard;
        this.guardId = guardId;
        this.units = units;
        this.operations = operations;
        this.bytes = bytes;
        this.refused = refused;
    }

    String dimensions(
        String counter,
        long authorization)
    {
        final SortedMap<String, String> dimensions = new TreeMap<>();
        add(dimensions, "limit", limit);
        add(dimensions, "counter", counter);
        add(dimensions, "measure", measure);
        add(dimensions, bindingAttributes, authorization);
        add(dimensions, limitAttributes, authorization);

        final StringJoiner label = new StringJoiner(",");
        dimensions.forEach((name, value) -> label.add(name + "=" + value));
        return label.toString();
    }

    void admitted(
        String dimensions,
        long admittedUnits,
        long transferred)
    {
        record(units, dimensions, admittedUnits);
        record(operations, dimensions, 1L);
        record(bytes, dimensions, transferred);
    }

    void refused(
        String dimensions)
    {
        record(refused, dimensions, 1L);
    }

    private void add(
        Map<String, String> dimensions,
        List<AttributeConfig> attributes,
        long authorization)
    {
        if (attributes != null)
        {
            for (AttributeConfig attribute : attributes)
            {
                add(dimensions, attribute.name, resolve(attribute.value, authorization));
            }
        }
    }

    // null when the value refers to something that is not known here
    private String resolve(
        String value,
        long authorization)
    {
        String resolved = value;

        if (value.contains("${"))
        {
            final Matcher matcher = REFERENCE.matcher(value);
            final StringBuilder result = new StringBuilder();
            boolean complete = true;

            while (complete && matcher.find())
            {
                final String guard = matcher.group("guard");
                final GuardHandler handler = supplyGuard.apply(guard != null ? resolveId.applyAsLong(guard) : guardId);
                final String found = handler != null
                    ? lookup(handler, matcher.group("attribute"), authorization)
                    : null;

                complete = found != null;
                if (complete)
                {
                    matcher.appendReplacement(result, Matcher.quoteReplacement(found));
                }
            }

            resolved = complete ? matcher.appendTail(result).toString() : null;
            resolved = resolved != null && resolved.contains("${") ? null : resolved;
        }

        return resolved;
    }

    private static String lookup(
        GuardHandler guard,
        String attribute,
        long authorization)
    {
        String found = null;

        if (attribute == null)
        {
            found = guard.identity(authorization);
        }
        else
        {
            final JsonValue value = guard.attribute(authorization, attribute);
            found = value instanceof JsonString string ? string.getString()
                : value instanceof JsonNumber number ? number.toString()
                : null;
        }

        return found;
    }

    private static void add(
        Map<String, String> dimensions,
        String name,
        String value)
    {
        if (value != null && !value.isEmpty())
        {
            // commas separate dimensions
            dimensions.put(name, value.replace(',', '_'));
        }
    }

    private static void record(
        Recorder recorder,
        String dimensions,
        long value)
    {
        if (recorder != null && value != 0L)
        {
            recorder.record(dimensions, value);
        }
    }

    @FunctionalInterface
    interface Recorder
    {
        void record(
            String dimensions,
            long value);
    }
}
