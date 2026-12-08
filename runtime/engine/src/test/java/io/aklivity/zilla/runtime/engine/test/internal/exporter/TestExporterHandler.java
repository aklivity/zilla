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
package io.aklivity.zilla.runtime.engine.test.internal.exporter;

import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.stream.Collectors.joining;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.aklivity.zilla.config.engine.AttributeConfig;
import io.aklivity.zilla.config.engine.ExporterConfig;
import io.aklivity.zilla.config.engine.test.internal.exporter.config.TestExporterOptionsConfig;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.function.MessageReader;
import io.aklivity.zilla.runtime.engine.event.EventFormatter;
import io.aklivity.zilla.runtime.engine.exporter.ExporterHandler;
import io.aklivity.zilla.runtime.engine.internal.types.event.EventFW;
import io.aklivity.zilla.runtime.engine.metrics.Collector;

class TestExporterHandler implements ExporterHandler
{
    private static final long DRAIN_TIMEOUT_NANOS = SECONDS.toNanos(3L);
    private static final String ENGINE_STOPPED_NAME = "ENGINE_STOPPED";

    private final EngineContext context;
    private final TestExporterOptionsConfig options;
    private final MessageReader readEvent;
    private final EventFormatter formatter;
    private final EventFW eventRO = new EventFW();
    private final TestExporterMetrics metrics;
    private final List<AttributeConfig> attributes;

    private int eventIndex;
    private boolean engineStopped;
    private String failure;

    TestExporterHandler(
        EngineContext context,
        ExporterConfig exporter,
        List<AttributeConfig> attributes,
        Collector collector)
    {
        this.context = context;
        this.attributes = attributes;
        this.readEvent = context.supplyEventReader();
        this.formatter = context.supplyEventFormatter();
        this.options = (TestExporterOptionsConfig) exporter.options;
        this.metrics = options.metrics != null
            ? new TestExporterMetrics(collector, context::supplyLocalName, exporter.namespace, options.metrics)
            : null;
    }

    @Override
    public void start()
    {
    }

    @Override
    public int export()
    {
        if (metrics != null)
        {
            metrics.update();
        }

        return readEvent.read(this::handleEvent, 1);
    }

    @Override
    public void stop()
    {
        drainEvents();
        verifyEvents();
        verifyMetrics();
        verifyAttributes();
    }

    private void drainEvents()
    {
        final long deadline = System.nanoTime() + DRAIN_TIMEOUT_NANOS;

        try
        {
            int read;
            do
            {
                read = readEvent.read(this::handleEvent, Integer.MAX_VALUE);

                if (read == 0)
                {
                    Thread.onSpinWait();
                }
            }
            while ((read > 0 || awaitingEvents()) && System.nanoTime() < deadline);
        }
        catch (RuntimeException ex)
        {
            if (awaitingEvents())
            {
                recordFailure(String.format("event read failed: %s", ex));
            }
        }
    }

    private boolean awaitingEvents()
    {
        return options.events != null &&
            eventIndex < options.events.size() &&
            !engineStopped;
    }

    private void verifyEvents()
    {
        if (failure != null)
        {
            throw new AssertionError(failure);
        }

        if (options.events != null && eventIndex < options.events.size())
        {
            final List<TestExporterOptionsConfig.Event> missing = options.events.subList(eventIndex, options.events.size());

            throw new AssertionError(String.format("expected %d events, saw %d, missing: %s",
                options.events.size(), eventIndex, missing.stream()
                    .map(e -> String.format("%s %s %s %s", e.qName, e.id, e.name, e.message))
                    .collect(joining("; "))));
        }
    }

    private void recordFailure(
        String message)
    {
        if (failure == null)
        {
            failure = message;
        }
    }

    private void verifyAttributes()
    {
        if (options.attributes != null)
        {
            for (Map.Entry<String, String> expected : options.attributes.entrySet())
            {
                String actual = attributes.stream()
                    .filter(a -> expected.getKey().equals(a.name))
                    .map(a -> a.value)
                    .findFirst()
                    .orElse(null);

                if (!Objects.equals(expected.getValue(), actual))
                {
                    throw new IllegalStateException(String.format("attribute mismatch, %s expected: %s, actual: %s",
                        expected.getKey(), expected.getValue(), actual));
                }
            }
        }
    }

    private void verifyMetrics()
    {
        if (metrics != null)
        {
            try
            {
                metrics.update();
            }
            catch (RuntimeException ex)
            {
                // metrics may no longer be readable once the engine is closing, keep the latest observed values
            }

            String mismatches = metrics.mismatches();
            if (mismatches != null)
            {
                throw new IllegalStateException(String.format("metrics mismatch:%s", mismatches));
            }
        }
    }

    private boolean excluded(
        String qname,
        String id,
        String name,
        String message)
    {
        boolean excluded = false;

        if (options.filter != null)
        {
            for (TestExporterOptionsConfig.EventMatcher matcher : options.filter.exclude)
            {
                excluded |= (matcher.qName == null || matcher.qName.equals(qname)) &&
                    (matcher.id == null || matcher.id.equals(id)) &&
                    (matcher.name == null || matcher.name.equals(name)) &&
                    (matcher.message == null || matcher.message.equals(message));
            }
        }

        return excluded;
    }

    private void handleEvent(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        if (options.events == null && metrics != null)
        {
            return;
        }

        final EventFW event = eventRO.wrap(buffer, index, index + length);

        String qname = context.supplyQName(event.namespacedId());
        String id = context.supplyLocalName(event.id());
        String name = context.supplyEventName(event.id());
        String message = formatter.format(msgTypeId, buffer, index, length);

        if (!excluded(qname, id, name, message))
        {
            engineStopped |= ENGINE_STOPPED_NAME.equals(name);

            assertEvent(qname, id, name, message);
        }
    }

    private void assertEvent(
        String qname,
        String id,
        String name,
        String message)
    {
        if (options.events == null || options.events.isEmpty())
        {
            recordFailure(String.format("event not expected: %s %s %s %s", qname, id, name, message));
        }
        else if (eventIndex < options.events.size())
        {
            TestExporterOptionsConfig.Event e = options.events.get(eventIndex);
            if (qname.equals(e.qName) && id.equals(e.id) && name.equals(e.name) && message.equals(e.message))
            {
                eventIndex++;
            }
            else if (!ENGINE_STOPPED_NAME.equals(name))
            {
                recordFailure(String.format("event mismatch, expected: %s %s %s %s, actual: %s %s %s %s",
                    e.qName, e.id, e.name, e.message, qname, id, name, message));
                eventIndex++;
            }

            if (eventIndex == options.events.size())
            {
                TestExporter.eventsLatch.countDown();
            }
        }
    }
}
